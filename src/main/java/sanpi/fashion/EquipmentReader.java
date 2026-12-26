package sanpi.fashion;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import java.util.*;

/** Only reads original NBT and loaded JW memory; never loads or writes player YAML. */
final class EquipmentReader {
    private final FashionPlugin plugin;
    final PlatformItems platform;
    private boolean jwWarned;
    EquipmentReader(FashionPlugin plugin) throws ReflectiveOperationException {
        this.plugin=plugin;
        platform=new PlatformItems();
    }
    String exact(ItemStack item) {
        return WardrobeMenu.empty(item) ? null : platform.read(item);
    }
    String skin(ItemStack item) {
        String value=exact(item);
        return value==null?plugin.legacy.match(item):value;
    }
    @SuppressWarnings("unchecked")
    Map<String,String> read(Player player) {
        Map<String,String> result=new LinkedHashMap<>();
        if(plugin.getConfig().getBoolean("sources.main-hand",true))add(result,"main-hand",player.getInventory().getItemInMainHand());
        if(plugin.getConfig().getBoolean("sources.off-hand",true))add(result,"off-hand",player.getInventory().getItemInOffHand());
        if(plugin.getConfig().getBoolean("sources.armor",true)){
            ItemStack[] armor=player.getInventory().getArmorContents();String[] names={"feet","legs","chest","head"};
            for(int i=0;i<Math.min(armor.length,4);i++)add(result,names[i],armor[i]);
        }
        if(!plugin.getConfig().getBoolean("jw.enabled",false))return result;
        Plugin ilo=Bukkit.getPluginManager().getPlugin("ILOCore");if(ilo==null||!ilo.isEnabled())return result;
        try{
            Object module=ilo.getClass().getMethod("getJewelryModule").invoke(ilo);
            // Public API only. Missing API fails closed instead of probing private caches.
            Map<String,ItemStack> equipped=(Map<String,ItemStack>)module.getClass().getMethod("getEquippedSnapshot",UUID.class).invoke(module,player.getUniqueId());
            List<String> allowed=plugin.getConfig().getStringList("jw.slots");
            for(Map.Entry<String,ItemStack> entry:equipped.entrySet())if(allowed.contains("*")||allowed.contains(entry.getKey()))add(result,"jw:"+entry.getKey(),entry.getValue());
            return result;
        }catch(Exception|LinkageError e){if(!jwWarned){jwWarned=true;plugin.getLogger().warning("JW公开接口不可用，请安装配套ILOCore；不会读取私有缓存或存档: "+e);}}
        return result;
    }
    private void add(Map<String,String> result,String slot,ItemStack item){String skin=skin(item);if(skin!=null)result.put(slot,skin);}
    ItemStack make(String name)throws Exception {
        return withSkin(new ItemStack(Material.PAPER),name);
    }
    ItemStack withSkin(ItemStack base,String name)throws Exception {
        return platform.write(base,name);
    }
}
