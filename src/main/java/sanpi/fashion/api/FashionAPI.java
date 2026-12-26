package sanpi.fashion.api;
import org.bukkit.Bukkit;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import sanpi.fashion.FashionPlugin;
import java.util.*;

/** Obtain via Bukkit ServicesManager.load(FashionAPI.class). Main thread only. */
public final class FashionAPI {
    private final FashionPlugin plugin;public FashionAPI(FashionPlugin plugin){this.plugin=plugin;}
    private void main(){if(!Bukkit.isPrimaryThread())throw new IllegalStateException("FashionAPI requires server main thread");}
    public String getItemSkin(ItemStack item){main();return plugin.readExactSkin(item);}
    public String resolveItemSkin(ItemStack item){main();return plugin.readSkin(item);}
    public ItemStack setItemSkin(ItemStack item,String skin){main();return plugin.writeSkin(item,skin);}
    public Set<String> getSkins(){main();return Collections.unmodifiableSet(new LinkedHashSet<>(plugin.skinNames()));}
    public String getSkinCategory(String skin){main();return plugin.category(skin);}
    public Map<String,String> getEquippedSkins(Player player){main();return Collections.unmodifiableMap(plugin.selected(player));}
    /** Open the owner's vanilla wardrobe, respecting the same permissions as /fashion. */
    public boolean openWardrobe(Player player){main();return plugin.openWardrobe(player);}
    /** Defensive copies by stable slot ID, including hidden and retired slots, without GUI lore. */
    public Map<String,ItemStack> getWardrobeItems(Player player){main();return plugin.wardrobeItems(player);}
    public Set<String> getHiddenWardrobeSlots(Player player){main();return plugin.hiddenWardrobeSlots(player);}
    public boolean openShop(Player player){main();return plugin.openShop(player,false);}
    public boolean openCollection(Player player){main();return plugin.openShop(player,true);}
    public boolean tryOn(Player player,String skin){main();return plugin.preview(player,skin);}
    public boolean cancelTryOn(Player player){main();return plugin.cancelPreview(player);}
    /** Presents the in-game price confirmation. Cannot debit directly. */
    public boolean requestPurchase(Player player,String skin){main();return plugin.requestPurchase(player,skin);}
    public Set<String> getOwnedSkins(Player player){main();return plugin.collection(player);}
    public Map<String,String> getEquippedCollection(Player player){main();return plugin.wardrobeCollections(player);}
    public boolean equipOwned(Player player,String skin,String slot){main();return plugin.equipCollection(player,skin,slot);}
    public void updatePlayer(Player player){main();plugin.invalidate(player.getUniqueId());}
    /** Send a one-shot clip to a single observer of an attached Citizens NPC. */
    public boolean playNpcAction(Player viewer,LivingEntity npc,String clip,boolean faceViewer){
        main();return plugin.playNpcAction(viewer,npc,clip,faceViewer);
    }
    public void setEntitySkins(LivingEntity entity,List<String> skins){main();plugin.entitySkins(entity,skins);}
    public void clearEntitySkins(LivingEntity entity){main();plugin.entitySkins(entity,null);}
}
