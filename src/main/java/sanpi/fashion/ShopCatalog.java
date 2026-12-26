package sanpi.fashion;

import java.util.*;
import org.bukkit.configuration.ConfigurationSection;

/** Price entries are keyed by exact asset names. Model labels have no authority. */
final class ShopCatalog {
    static final class Offer {
        final String skin,label,permission;
        final int price;
        Offer(String skin,String label,int price,String permission) {
            if(skin==null||skin.trim().isEmpty()||skin.length()>512||label.trim().isEmpty()||price<1)
                throw new IllegalArgumentException("shop.yml 商品名称或价格无效");
            this.skin=skin;this.label=label;this.price=price;this.permission=permission;
        }
    }
    final boolean enabled,publicPreview;
    final int seconds;
    final Map<String,Offer> offers;
    final Set<String> missing;
    ShopCatalog(ConfigurationSection cfg, Set<String> models, Map<String,Integer> imported) {
        for(String key:Arrays.asList("enabled","public-preview","import-prices-as-points")){
            if(cfg.contains(key)&&!cfg.isBoolean(key))throw new IllegalArgumentException("shop.yml "+key+" 应为 true 或 false");
        }
        enabled=cfg.getBoolean("enabled",true);
        publicPreview=cfg.getBoolean("public-preview",false);
        if(cfg.contains("preview-seconds")&&!cfg.isInt("preview-seconds"))
            throw new IllegalArgumentException("shop.yml 试穿时间必须是整数");
        seconds=cfg.getInt("preview-seconds",30);
        if(seconds<1||seconds>600)throw new IllegalArgumentException("试穿时间应在 1 至 600 秒之间");
        Map<String,Offer> entries=new LinkedHashMap<>();
        Set<String> exclusions=new LinkedHashSet<>(),unknown=new LinkedHashSet<>();
        if(cfg.contains("items")&&!cfg.isList("items"))throw new IllegalArgumentException("shop.yml items 必须是列表");
        for(Object raw:cfg.getList("items",Collections.emptyList())){
            if(!(raw instanceof Map))throw new IllegalArgumentException("shop.yml 商品必须是配置项");
            Map<?,?> item=(Map<?,?>)raw;
            String skin=property(item,"skin",null);
            if(skin==null||!exclusions.add(skin))throw new IllegalArgumentException("shop.yml 模型未填写或重复 "+skin);
            if(item.containsKey("enabled")&&!(item.get("enabled") instanceof Boolean))
                throw new IllegalArgumentException("shop.yml 商品 enabled 必须为布尔值");
            if(Boolean.FALSE.equals(item.get("enabled")))continue;
            if(!(item.get("price") instanceof Integer))throw new IllegalArgumentException("shop.yml 点券价格必须为正整数 "+skin);
            Offer offer=new Offer(skin,property(item,"name",skin),(Integer)item.get("price"),property(item,"permission","").trim());
            if(!models.contains(skin)){unknown.add(skin);continue;}
            entries.put(skin,offer);
        }
        if(cfg.getBoolean("import-prices-as-points",false)) {
            imported.forEach((skin,price)->{
                if(models.contains(skin)&&!exclusions.contains(skin))
                    entries.put(skin,new Offer(skin,skin,price,""));
            });
        }
        missing=Collections.unmodifiableSet(unknown);
        offers=Collections.unmodifiableMap(entries);
    }
    private static String property(Map<?,?> item,String key,String fallback) {
        if(!item.containsKey(key))return fallback;
        Object val=item.get(key);
        if(!(val instanceof String))throw new IllegalArgumentException("shop.yml "+key+" 应为字符串");
        return (String)val;
    }
}
