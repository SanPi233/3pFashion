package sanpi.fashion;
import sanpi.fashion.model.ArmourModel;
import sanpi.fashion.model.FashionCapabilities;
import sanpi.fashion.model.BbMesh;
import sanpi.fashion.model.SkinRig;
import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

public final class ModelLibrary {
    public static final class Asset {
        public final String name, hash, extension,group;
        public final byte[] bytes;
        public final int requiredFlags;
        final Set<String> animations=new HashSet<>();
        Asset(String n,String h,String e,String g,byte[] b,int flags){name=n;hash=h;extension=e;group=g;bytes=b;requiredFlags=flags;}
        public boolean supportedBy(int flags){return (flags & requiredFlags)==requiredFlags;}
    }
    public final Map<String,Asset> assets=new LinkedHashMap<>();
    public final List<String> errors=new ArrayList<>();
    final Set<String> duplicates=new HashSet<>(),rejected=new HashSet<>();
    public ModelLibrary(Path root)throws IOException {
        List<Path> paths=new ArrayList<>();try(java.util.stream.Stream<Path> stream=Files.walk(root)){stream.filter(p->Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)).sorted().forEach(paths::add);}
        for(Path p:paths){String fn=p.getFileName().toString();int dot=fn.lastIndexOf('.');if(dot<0)continue;
            String ext=fn.substring(dot+1).toLowerCase(Locale.ROOT),name=fn.substring(0,dot);
            if(!Arrays.asList("armour","dragonarmourers","bbmodel").contains(ext))continue;
            try {
                if(Files.size(p)>16*1024*1024)throw new IOException("文件超过16MiB");
                byte[] b=Files.readAllBytes(p);
                String type;int flags=0;Set<String> actions=new HashSet<>();
                if(ext.equals("bbmodel")){
                    JsonObject j=new JsonParser().parse(new String(b,StandardCharsets.UTF_8)).getAsJsonObject();
                    if(!j.has("elements")||!j.has("outliner"))throw new IOException("缺少 elements/outliner");
                    Map<String,BbMesh> meshes=BbMesh.readModel(j);
                    if(!meshes.isEmpty()){
                        SkinRig.read(j,meshes);
                        flags|=FashionCapabilities.BB_MESH;
                    }
                    if(j.has("animations")&&j.get("animations").isJsonArray())for(JsonElement item:j.getAsJsonArray("animations")){
                        if(!item.isJsonObject()||!item.getAsJsonObject().has("name"))continue;
                        String clip=item.getAsJsonObject().get("name").getAsString().toLowerCase(Locale.ROOT);
                        actions.add(clip);actions.add(clip.substring(clip.lastIndexOf('.')+1));
                    }
                    type=j.has("setting")&&j.getAsJsonObject("setting").has("type")?j.getAsJsonObject("setting").get("type").getAsString():"outfit";
                }else type=ArmourModel.read(b).type;
                if(assets.containsKey(name)||duplicates.contains(name)){duplicates.add(name);assets.remove(name);throw new IOException("模型名重复，拒绝选择任意一份");}
                assets.put(name,new Asset(name,sha256(b),ext,category(name,type),b,flags));
                assets.get(name).animations.addAll(actions);
            }catch(Exception e){rejected.add(name);errors.add(p+" - "+e.getMessage());}
        }
    }
    private static String category(String name,String type){
        if(name.contains("特效"))return "effect";if(name.contains("背饰"))return "back";
        String t=type.toLowerCase(Locale.ROOT).replace("armourers:","");
        if(Arrays.asList("head","chest","legs","feet").contains(t))return t;
        if(t.equals("wings"))return "back";
        if(Arrays.asList("sword","shield","bow","pickaxe","axe","shovel","hoe","item").contains(t))return "weapon";
        return "body";
    }
    public static String sha256(byte[] bytes) {
        try{StringBuilder s=new StringBuilder();for(byte v:MessageDigest.getInstance("SHA-256").digest(bytes))s.append(String.format("%02x",v&255));return s.toString();}catch(Exception e){throw new IllegalStateException(e);}
    }
}
