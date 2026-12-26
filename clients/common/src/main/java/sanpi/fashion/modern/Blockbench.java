package sanpi.fashion.modern;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.imageio.*;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import sanpi.fashion.model.BbMesh;
import sanpi.fashion.modern.Outfit.Buffer;
import static sanpi.fashion.modern.Outfit.*;

/** Embedded BBModel textures, articulated groups, textured cubes and free meshes. No file or URL lookups. */
final class Blockbench {
    private static final String[] SIDES = {"down","up","north","south","west","east"};
    private static final float DEG = (float)Math.PI / 180;
    private final Outfit result;
    private final Map<String,JsonObject> elements = new HashMap<>();
    private final Map<String,BbMesh> meshes;
    private final Map<String,Clip> clips;
    private final Set<String> animated = new HashSet<>();
    private int nodeCount;
    private record Key(float time, Vector3f value, boolean step,boolean catmull) {}
    private record Clip(float length, boolean loop, Map<String,List<Key>> tracks) {}
    private record Group(String id, Vector3f origin, Vector3f rotation) {}
    private record Pose(Bone bone, List<Group> path, Map<String,Clip> clips) implements Transform {
        public Matrix4f pose(float seconds, String motion, NpcPerformance.Frame overlay) {
            Clip clip = clips.get(motion);
            if (clip == null && motion.equals("run")) clip = clips.get("walk");
            if (clip == null) clip = clips.get("idle");
            Clip action = overlay == null ? null : clips.get(overlay.clip());
            if (clip != null) seconds = clip.loop ? seconds % clip.length : Math.min(seconds, clip.length);
            Matrix4f m = new Matrix4f().scale(-1,-1,1);
            switch (bone) {
                case LEFT_ARM -> m.translate(5,-22,0);
                case RIGHT_ARM -> m.translate(-5,-22,0);
                case LEFT_LEG -> m.translate(2,-12,0);
                case RIGHT_LEG -> m.translate(-2,-12,0);
                default -> m.translate(0,-24,0);
            }
            for (Group g : path) {
                Vector3f offset = mix(clip, action, g.id, "position", seconds, overlay);
                Vector3f angles = mix(clip, action, g.id, "rotation", seconds, overlay);
                Vector3f scale = mix(clip, action, g.id, "scale", seconds, overlay);
                if (offset != null) m.translate(offset);
                m.translate(g.origin);
                Vector3f r = g.rotation;
                if (angles != null) r = angles.add(r);
                m.rotateZYX(r.z*DEG, r.y*DEG, r.x*DEG);
                if (scale != null) m.scale(scale);
                m.translate(-g.origin.x,-g.origin.y,-g.origin.z);
            }
            return m;
        }
    }

    Blockbench(Outfit out, byte[] raw) throws IOException {
        result = out;
        JsonObject root = JsonParser.parseString(new String(raw,StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject resolution = obj(root,"resolution");
        for (JsonElement e : array(root,"textures")) texture(e.getAsJsonObject(), resolution);
        meshes = BbMesh.readModel(root);
        for (JsonElement e : array(root,"elements")) {
            JsonObject element = e.getAsJsonObject();
            if (bool(element,"visibility",true)) elements.put(str(element,"uuid",""),element);
        }
        clips = animation(root);
        masks(root);
        for (JsonElement e : array(root,"outliner")) visit(e, null, List.of());
        compact();
    }

    private record Draw(Bone bone,int texture,List<Group> animated) {}
    /** Bake the static tail into vertices. Only an animated ancestor needs a per-frame matrix. */
    private void compact() {
        Map<Draw,List<float[]>> joined=new LinkedHashMap<>();
        Vector3f tmp=new Vector3f();
        for (Batch batch : result.batches) {
            var path=((Pose)batch.transform()).path;
            int split=path.size();
            while (split>0 && !animated.contains(path.get(split-1).id)) split--;
            var staticPart=new Matrix4f();
            for (int i=split; i<path.size(); i++) {
                var g=path.get(i);
                Vector3f o=g.origin, r=g.rotation;
                staticPart.translate(o).rotateZYX(r.z*DEG,r.y*DEG,r.x*DEG).translate(-o.x,-o.y,-o.z);
            }
            float[] a=batch.vertices();
            for (int i=0;i<a.length;i+=STRIDE) {
                staticPart.transformPosition(a[i],a[i+1],a[i+2],tmp);
                a[i]=tmp.x;a[i+1]=tmp.y;a[i+2]=tmp.z;
                staticPart.transformDirection(a[i+5],a[i+6],a[i+7],tmp);
                a[i+5]=tmp.x;a[i+6]=tmp.y;a[i+7]=tmp.z;
            }
            Draw key=new Draw(batch.bone(),batch.texture(),List.copyOf(path.subList(0,split)));
            joined.computeIfAbsent(key,k->new ArrayList<>()).add(a);
        }
        result.batches.clear();
        joined.forEach((key,arrays)->{
            float[] data=arrays.get(0);
            if (arrays.size()>1) {
                data=new float[arrays.stream().mapToInt(a->a.length).sum()];
                int p=0;
                for(float[] array:arrays) {
                    System.arraycopy(array,0,data,p,array.length);
                    p+=array.length;
                }
            }
            Pose pose=new Pose(key.bone,key.animated,clips);
            Transform transform=pose;
            if (key.animated.isEmpty()) {
                Matrix4f baked=pose.pose(0,false);
                transform=(time,motion,action)->baked;
            }
            result.batches.add(new Batch(key.bone,key.texture,0,data,transform));
        });
    }

    private void masks(JsonObject root) {
        String[] names = {"Head","Chest","LeftArm","RightArm","LeftLeg","RightLeg"};
        String[] legacy = {"Head","Chest","ArmLeft","ArmRight","LegLeft","LegRight"};
        JsonObject setting = obj(root,"setting");
        for (int i=0; i<names.length; ++i) {
            Bone part = Bone.values()[i];
            boolean both = bool(setting,"hide"+legacy[i],false);
            if (both || bool(root,"hide"+names[i],false)) result.hide.add(part);
            if (both || bool(root,"hide"+(i>3 ? "Legs" : names[i])+"Layer",false)) result.hideOverlay.add(part);
            if ((i==2 || i==3) && bool(root,"hideChestLayer",false)) result.hideOverlay.add(part);
        }
        if (bool(root,"hideLeftItem",false) || bool(setting,"hideLeftItem",false)) result.mask |= Outfit.HIDE_LEFT;
        if (bool(root,"hideRightItem",false) || bool(setting,"hideRightItem",false)) result.mask |= Outfit.HIDE_RIGHT;
        if (bool(root,"hideCape",false)) result.mask |= Outfit.HIDE_CAPE;
        if (bool(root,"hideElytra",false)) result.mask |= Outfit.HIDE_ELYTRA;
        if (bool(root,"hideHeadArmour",false)) result.mask |= Outfit.HIDE_HEAD_ARMOR;
        if (bool(root,"hideChestArmour",false)) result.mask |= Outfit.HIDE_CHEST_ARMOR;
        if (bool(root,"hideLegsArmour",false)) result.mask |= Outfit.HIDE_LEGS_ARMOR;
        if (bool(root,"hideFeetArmour",false)) result.mask |= Outfit.HIDE_FEET_ARMOR;
    }

    private void texture(JsonObject entry, JsonObject resolution) throws IOException {
        String source = str(entry,"source","");
        if (!source.startsWith("data:image/png;base64,") || result.textures.size() >= 128)
            throw new IOException("Expected embedded PNG");
        byte[] png = Base64.getDecoder().decode(source.substring(source.indexOf(',')+1));
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(png))) {
            ImageReader reader = ImageIO.getImageReadersByFormatName("png").next();
            try {
                reader.setInput(input);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w < 1 || h < 1 || w > 4096 || h > 4096) throw new IOException("Texture dimensions");
                result.charge(w*h*4 + png.length);
                if (reader.read(0) == null) throw new IOException("Invalid PNG");
            } finally { reader.dispose(); }
        }
        int uw = (int)num(entry,"uv_width",num(resolution,"width",16));
        int uh = (int)num(entry,"uv_height",num(resolution,"height",16));
        result.textures.add(new Texture(png,Math.max(1,uw),Math.max(1,uh)));
    }

    private void visit(JsonElement node, Bone bone, List<Group> path) throws IOException {
        if (path.size() >= 96 || ++nodeCount > 65536) throw new IOException("Group nesting or node count");
        boolean leaf = node.isJsonPrimitive();
        JsonObject o = leaf ? elements.get(node.getAsString()) : node.getAsJsonObject();
        if (o == null || !bool(o,"visibility",true)) return;
        if (bone == null) bone = bone(str(o,"name",""));
        String id = str(o,"uuid","");
        Vector3f origin = vector(o,"origin"), rotation = vector(o,"rotation");
        List<Group> next = new ArrayList<>(path);
        if (origin.lengthSquared()!=0 || rotation.lengthSquared()!=0 || !clips.isEmpty())
            next.add(new Group(id,origin,rotation));
        if (!leaf) {
            for (JsonElement child : array(o,"children")) visit(child,bone,next);
            return;
        }
        Transform transform = new Pose(bone, next, clips);
        if (meshes.containsKey(id)) mesh(meshes.get(id),bone,transform);
        else if ("cube".equals(str(o,"type","cube"))) cube(o,bone,transform);
    }
    private static Bone bone(String name) {
        return switch (name.toLowerCase(Locale.ROOT).replace("_","").replace(" ","")) {
            case "head" -> Bone.HEAD;
            case "body","chest" -> Bone.BODY;
            case "leftarm","leftforearm" -> Bone.LEFT_ARM;
            case "rightarm","rightforearm" -> Bone.RIGHT_ARM;
            case "leftleg","leftforeleg" -> Bone.LEFT_LEG;
            case "rightleg","rightforeleg" -> Bone.RIGHT_LEG;
            default -> Bone.ROOT;
        };
    }

    private void mesh(BbMesh mesh, Bone bone, Transform transform) throws IOException {
        for (var part : mesh.batches.entrySet()) {
            Buffer buf = result.new Buffer();
            Texture t = result.textures.get(part.getKey());
            float[] a = part.getValue();
            for (int i=0; i<a.length; i+=15) {
                Vector3f normal = new Vector3f(a[i+5]-a[i],a[i+6]-a[i+1],a[i+7]-a[i+2])
                        .cross(a[i+10]-a[i],a[i+11]-a[i+1],a[i+12]-a[i+2]);
                if (normal.lengthSquared() < 1e-14F) continue;
                normal.normalize();
                for (int k=0; k<4; ++k) {
                    int j = i+5*Math.min(k,2); // The fourth corner repeats the third for the quad pipeline.
                    buf.put(a[j],a[j+1],a[j+2],a[j+3]/t.width(),a[j+4]/t.height(),normal.x,normal.y,normal.z,-1,false);
                }
            }
            buf.finish(bone,part.getKey(),0,transform);
        }
    }

    private void cube(JsonObject o, Bone bone, Transform transform) throws IOException {
        Vector3f from = vector(o,"from"), to = vector(o,"to");
        float d = num(o,"inflate",0);
        JsonObject faces = obj(o,"faces");
        Map<Integer,Buffer> buffers = new LinkedHashMap<>();
        for (int f=0; f<SIDES.length; ++f) {
            JsonObject face = obj(faces,SIDES[f]);
            int index = (int)num(face,"texture",-1);
            if (index < 0 || index >= result.textures.size()) continue;
            Texture t = result.textures.get(index);
            Buffer buf = buffers.computeIfAbsent(index, ignored -> result.new Buffer());
            JsonArray uv = array(face,"uv");
            int turn = (int)num(face,"rotation",0)/90;
            for (int k=0; k<4; ++k) {
                int u = (k+turn)&3;
                int[] p = FACE[f][k];
                buf.put(p[0]==0?from.x-d:to.x+d,p[1]==0?from.y-d:to.y+d,p[2]==0?from.z-d:to.z+d,
                        at(uv,u==0||u==3 ? 0:2)/t.width(),at(uv,u<2 ? 3:1)/t.height(),
                        f==4?-1:f==5?1:0,f==0?-1:f==1?1:0,f==2?-1:f==3?1:0,-1,false);
            }
        }
        for (var part : buffers.entrySet()) part.getValue().finish(bone,part.getKey(),0,transform);
    }

    private Map<String,Clip> animation(JsonObject root) throws IOException {
        Map<String,Clip> clips = new HashMap<>();
        int count = 0;
        int named = 0;
        for (JsonElement e : array(root,"animations")) {
            if (!e.isJsonObject()) continue;
            JsonObject o = e.getAsJsonObject();
            String name = str(o,"name","").toLowerCase(Locale.ROOT);
            if (name.isEmpty() || name.length()>512) continue;
            if (++named > 1024) throw new IOException("Too many animation clips");
            float last = .05F;
            Map<String,List<Key>> tracks = new HashMap<>();
            for (var entry : obj(o,"animators").entrySet()) {
                if (!entry.getValue().isJsonObject() || entry.getKey().length()>256) continue;
                for (JsonElement f : array(entry.getValue().getAsJsonObject(),"keyframes")) {
                    if (!f.isJsonObject()) continue;
                    JsonObject key = f.getAsJsonObject();
                    String channel = str(key,"channel","");
                    if (!Set.of("position","rotation","scale").contains(channel)) continue;
                    JsonArray data = array(key,"data_points");
                    if (data.size() == 0 || !data.get(0).isJsonObject()) continue;
                    JsonObject point = data.get(0).getAsJsonObject();
                    if (++count > 50000) throw new IOException("Animation keyframes");
                    int base = channel.equals("scale") ? 1 : 0;
                    Vector3f v = new Vector3f(num(point,"x",base),num(point,"y",base),num(point,"z",base));
                    String interpolation=str(key,"interpolation","");
                    float time = Math.max(0,num(key,"time",0));
                    last = Math.max(time,last);
                    animated.add(entry.getKey());
                    tracks.computeIfAbsent(entry.getKey()+"/"+channel,x->new ArrayList<>())
                            .add(new Key(time,v,interpolation.equals("step"),interpolation.equals("catmullrom")));
                }
            }
            for (List<Key> track : tracks.values()) track.sort(Comparator.comparingDouble(Key::time));
            if (tracks.isEmpty()) continue;
            float length = num(o,"length",0);
            Clip clip = new Clip(length>0 ? Math.max(.05F,length) : last,
                    "loop".equals(str(o,"loop","loop")),tracks);
            // An exact name takes precedence over a namespaced clip's short alias.
            clips.put(name,clip);
            String alias = name.substring(name.lastIndexOf('.')+1);
            if (!alias.isEmpty()) clips.putIfAbsent(alias,clip);
        }
        clips.forEach((name,clip)->result.durations.put(name,clip.length));
        result.charge(count*128 + named*384);
        return clips;
    }
    /** A one-shot overrides only the channels it keys. The idle/walk cycle continues underneath. */
    private static Vector3f mix(Clip base, Clip action, String id, String channel, float seconds,
                                NpcPerformance.Frame frame) {
        Vector3f value = sample(base,id,channel,seconds);
        if (action == null || frame.weight()<=0) return value;
        Vector3f target = sample(action,id,channel,frame.time());
        if (target == null) return value;
        if (value == null) value = new Vector3f(channel.equals("scale") ? 1F : 0F);
        if (!channel.equals("rotation")) return value.lerp(target,frame.weight());
        return value.add(NpcPerformance.wrap(target.x-value.x)*frame.weight(),
                NpcPerformance.wrap(target.y-value.y)*frame.weight(),
                NpcPerformance.wrap(target.z-value.z)*frame.weight());
    }
    private static Vector3f sample(Clip clip,String id,String channel,float time) {
        if (clip == null) return null;
        List<Key> keys = clip.tracks.get(id+"/"+channel);
        if (keys == null) return null;
        int lo = 0, hi = keys.size();
        while (lo < hi) {
            int m = (lo+hi) >>> 1;
            if (keys.get(m).time > time) hi = m; else lo = m+1;
        }
        Key left = keys.get(Math.max(0,lo-1));
        Vector3f result = new Vector3f(left.value);
        if (left.step || lo==0 || lo==keys.size()) return result;
        Key right = keys.get(lo);
        float t=(time-left.time)/Math.max(1e-6F,right.time-left.time);
        if (!left.catmull) return result.lerp(right.value,t);
        Vector3f before=keys.get(Math.max(0,lo-2)).value;
        Vector3f after=keys.get(Math.min(keys.size()-1,lo+1)).value;
        return result.set(curve(before.x,left.value.x,right.value.x,after.x,t),
                curve(before.y,left.value.y,right.value.y,after.y,t),
                curve(before.z,left.value.z,right.value.z,after.z,t));
    }
    static float curve(float a,float b,float c,float d,float t) {
        return b + .5F*t*((c-a)+t*((2*a-5*b+4*c-d)+t*(3*(b-c)+d-a)));
    }
    private static JsonObject obj(JsonObject o,String k) { return o.has(k)&&o.get(k).isJsonObject()?o.getAsJsonObject(k):new JsonObject(); }
    private static JsonArray array(JsonObject o,String k) { return o.has(k)&&o.get(k).isJsonArray()?o.getAsJsonArray(k):new JsonArray(); }
    private static String str(JsonObject o,String k,String d) { return o.has(k)&&o.get(k).isJsonPrimitive()?o.get(k).getAsString():d; }
    private static boolean bool(JsonObject o,String k,boolean d) { return o.has(k)&&o.get(k).isJsonPrimitive()?o.get(k).getAsBoolean():d; }
    private static float num(JsonObject o,String k,float d) {
        try {
            float f=Float.parseFloat(str(o,k,""));
            return Float.isFinite(f) && Math.abs(f)<1e6F ? f : d;
        } catch (NumberFormatException ex) { return d; }
    }
    private static float at(JsonArray a,int i) { return i<a.size()?a.get(i).getAsFloat():0; }
    private static Vector3f vector(JsonObject o,String k) {
        JsonArray a=array(o,k);
        Vector3f v=new Vector3f(at(a,0),at(a,1),at(a,2));
        if (!v.isFinite() || v.lengthSquared()>1e10F) throw new IllegalArgumentException("Invalid model transform");
        return v;
    }
}
