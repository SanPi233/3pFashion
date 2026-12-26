package sanpi.fashion;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Entity-only bindings; atomic replacement, no player data. */
final class EntityBindingStore {
    private final Path file;
    EntityBindingStore(Path file){this.file=file;}
    Map<UUID,List<String>> load()throws Exception{
        Map<UUID,List<String>> result=new LinkedHashMap<>();if(!Files.exists(file))return result;
        YamlConfiguration yaml=new YamlConfiguration();yaml.load(file.toFile());
        if(yaml.getInt("version")!=1||!yaml.isConfigurationSection("entities"))throw new IOException("实体绑定文件格式错误："+file);
        for(String id:yaml.getConfigurationSection("entities").getKeys(false)){
            UUID uuid=UUID.fromString(id);Object raw=yaml.get("entities."+id);if(!(raw instanceof List))throw new IOException("实体模型必须是列表："+id);
            List<String> names=new ArrayList<>();for(Object name:(List<?>)raw){if(!(name instanceof String)||((String)name).isEmpty())throw new IOException("无效实体模型："+id);names.add((String)name);}if(names.size()>32)throw new IOException("实体模型超限："+id);result.put(uuid,names);
        }return result;
    }
    void save(Map<UUID,List<String>> bindings)throws IOException{
        YamlConfiguration yaml=new YamlConfiguration();yaml.set("version",1);yaml.createSection("entities");for(Map.Entry<UUID,List<String>> e:bindings.entrySet())yaml.set("entities."+e.getKey(),e.getValue());
        Files.createDirectories(file.getParent());Path tmp=Files.createTempFile(file.getParent(),"entity-bindings-",".tmp");try{yaml.save(tmp.toFile());try{Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(tmp);}
    }
}
