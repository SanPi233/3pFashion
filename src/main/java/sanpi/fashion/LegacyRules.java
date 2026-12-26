package sanpi.fashion;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Legacy rules are a separate, reversible overlay. Never rewrite player inventories while scanning. */
final class LegacyRules {
    final Map<String,String> lore=new LinkedHashMap<>();
    final Map<String,List<String>> entities=new LinkedHashMap<>();
    final Map<String,Integer> prices=new LinkedHashMap<>();
    final List<String> notes=new ArrayList<>();
    final Map<String,String> required=new LinkedHashMap<>();
    String unit="";

    String match(ItemStack stack) {
        if(lore.isEmpty()||WardrobeMenu.empty(stack)||!stack.hasItemMeta())return null;
        return resolve(stack.getItemMeta().getLore());
    }
    String resolve(List<String> lines){
        if(lines==null)return null;
        String match=null;
        for(String line:lines){
            String next=lore.get(NpcRules.normalize(line));
            if(next==null)continue;
            if(match!=null&&!match.equals(next))return null;
            match=next;
        }
        return match;
    }
    static LegacyRules convert(ConfigurationSection skin,ConfigurationSection shop,
                               Set<String> models,Set<String> localNames) {
        LegacyRules out=new LegacyRules();
        for(String kind:Arrays.asList("item","entity")){
            if(skin.contains(kind)&&!skin.isList(kind))throw new IllegalArgumentException("skin.yml "+kind+" 应为列表");
            Set<String> blocked=new HashSet<>();
            for(Object row:skin.getList(kind,Collections.emptyList())){
                String value=row instanceof String?(String)row:"";
                int pos=value.indexOf("<->");
                if(pos<=0||pos!=value.lastIndexOf("<->")||pos+3>=value.length()){
                    out.notes.add(kind+" 跳过无效映射 "+value);continue;
                }
                String key=NpcRules.normalize(value.substring(0,pos));
                String ref=value.substring(pos+3).trim();
                if(key.isEmpty()||ref.isEmpty()){out.notes.add(kind+" 忽略空映射");continue;}
                if(blocked.contains(key))continue;
                if(kind.equals("item")){
                    if(!models.contains(ref)){out.notes.add("物品模型缺失或冲突 "+ref);continue;}
                    if(out.lore.containsKey(key)&&!ref.equals(out.lore.get(key))){
                        blocked.add(key);out.lore.remove(key);out.notes.add("同名 Lore 指向不同模型 "+key);
                    }else out.lore.put(key,ref);
                } else {
                    if(localNames.contains(key)){out.notes.add("保留本服已有实体规则 "+key);continue;}
                    List<String> names=split(ref,models);
                    if(names==null){out.notes.add("实体模型缺失或分组不唯一 "+key+" -> "+ref);continue;}
                    if(out.entities.containsKey(key)&&!out.entities.get(key).equals(names)){
                        blocked.add(key);out.entities.remove(key);out.notes.add("同名实体规则冲突 "+key);
                    }else out.entities.put(key,names);
                }
            }
        }
        out.unit=shop.getString("Unit","");
        if(shop.contains("Price")&&!shop.isConfigurationSection("Price"))
            throw new IllegalArgumentException("shop.yml Price 应为价格表");
        ConfigurationSection prices=shop.getConfigurationSection("Price");
        if(prices!=null){
            Set<String> blocked=new HashSet<>();
            for(Map.Entry<String,Object> entry:prices.getValues(false).entrySet()){
                String key=entry.getKey(),decoded=key.replace('_',' ');
                if(!decoded.equals(key)&&models.contains(decoded)&&models.contains(key)){
                    out.notes.add("下划线与空格均能匹配，跳过价格 "+key);continue;
                }
                String name=models.contains(decoded)?decoded:key;
                if(!models.contains(name)){out.notes.add("商品模型缺失或冲突 "+key);continue;}
                Object raw=entry.getValue();
                if(!(raw instanceof Integer)||(Integer)raw<=0){
                    out.notes.add("价格不是正整数 "+key);continue;
                }
                if(blocked.contains(name))continue;
                if(out.prices.containsKey(name)&&!out.prices.get(name).equals(raw)){
                    blocked.add(name);out.prices.remove(name);out.notes.add("商品重价冲突 "+key);
                }else out.prices.put(name,(Integer)raw);
            }
        }
        return out;
    }

    /** A group may contain a filename with spaces. Accept only an unambiguous complete partition. */
    static List<String> split(String raw,Set<String> models) {
        String[] words=raw.trim().split("\\s+");
        int n=words.length;
        if(n>128 || raw.length()>4096)return null;
        int[] ways=new int[n+1],next=new int[n];ways[n]=1;
        for(int i=n-1;i>=0;i--){
            StringBuilder fragment=new StringBuilder();
            for(int j=i;j<n;j++){
                if(j>i)fragment.append(' ');
                fragment.append(words[j]);
                if(ways[j+1]>0&&models.contains(fragment.toString())){
                    ways[i]=Math.min(2,ways[i]+ways[j+1]);next[i]=j+1;
                    if(ways[i]>1)break;
                }
            }
        }
        if(ways[0]!=1)return null;
        List<String> result=new ArrayList<>();
        for(int i=0;i<n;i=next[i])result.add(String.join(" ",Arrays.copyOfRange(words,i,next[i])));
        return result.size()<=32?result:null;
    }
    private static Map<String,Object> row(String key,Object value) {
        Map<String,Object> entry=new LinkedHashMap<>();entry.put("key",key);entry.put("value",value);return entry;
    }
    private static List<Map<String,Object>> rows(Map<String,?> values){
        List<Map<String,Object>> rows=new ArrayList<>();
        values.forEach((key,value)->rows.add(row(key,value)));
        return rows;
    }
    String yaml(){
        YamlConfiguration cfg=new YamlConfiguration();
        cfg.set("format",1);cfg.set("unit",unit);
        cfg.set("models",rows(required));cfg.set("lore",rows(lore));cfg.set("entities",rows(entities));cfg.set("prices",rows(prices));
        return cfg.saveToString();
    }
    static YamlConfiguration read(Path file)throws Exception{
        YamlConfiguration cfg=new YamlConfiguration();
        cfg.options().pathSeparator('\u001f');
        if(Files.exists(file,LinkOption.NOFOLLOW_LINKS)){
            if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>8*1024*1024)
                throw new IOException("迁移配置异常 "+file.getFileName());
            cfg.load(file.toFile());
        }
        return cfg;
    }
    static LegacyRules load(Path file,ModelLibrary library)throws Exception{
        LegacyRules rules=new LegacyRules();YamlConfiguration cfg=read(file);
        if(cfg.getInt("format")!=1)throw new IOException("迁移清单版本不正确");
        rules.unit=cfg.getString("unit","");
        Set<String> valid=new HashSet<>();
        for(Map<?,?> row:cfg.getMapList("models")){
            String name=(String)row.get("key");
            ModelLibrary.Asset model=library.assets.get(name);
            if(model!=null&&model.hash.equals(row.get("value")))valid.add(name);
            else rules.notes.add("模型版本不符或已缺失，停用相关迁移映射 "+name);
        }
        for(Map<?,?> row:cfg.getMapList("lore"))if(valid.contains(row.get("value")))
            rules.lore.put((String)row.get("key"),(String)row.get("value"));
        for(Map<?,?> row:cfg.getMapList("entities")){
            List<?> names=(List<?>)row.get("value");
            if(!names.isEmpty()&&valid.containsAll(names)){
                List<String> skins=new ArrayList<>();for(Object name:names)skins.add((String)name);
                rules.entities.put((String)row.get("key"),skins);
            }
        }
        for(Map<?,?> row:cfg.getMapList("prices"))if(valid.contains(row.get("key"))){
            int price=(Integer)row.get("value");
            if(price>0)rules.prices.put((String)row.get("key"),price);
        }
        return rules;
    }
}
