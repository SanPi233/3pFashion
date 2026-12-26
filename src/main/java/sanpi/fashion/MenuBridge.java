package sanpi.fashion;

import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.inventory.*;
import java.lang.reflect.*;

/** InventoryView changed from a class to an interface. No invokevirtual against that type. */
final class MenuBridge {
    private static final Method TOP;
    static {
        try { TOP=InventoryView.class.getMethod("getTopInventory"); }
        catch(ReflectiveOperationException e) { throw new ExceptionInInitializerError(e); }
    }
    static boolean owns(InventoryView view, InventoryHolder holder) {
        if(view==null)return false;
        try{return ((Inventory)TOP.invoke(view)).getHolder()==holder;}
        catch(ReflectiveOperationException e){throw new IllegalStateException("无法检查界面归属",e);}
    }
    static boolean owns(HumanEntity player,InventoryHolder holder) {return owns(player.getOpenInventory(),holder);}
    static Material material(String legacy, short data) {
        if("STAINED_GLASS_PANE".equalsIgnoreCase(legacy)){
            String[] colors={"WHITE","ORANGE","MAGENTA","LIGHT_BLUE","YELLOW","LIME","PINK","GRAY",
                "LIGHT_GRAY","CYAN","PURPLE","BLUE","BROWN","GREEN","RED","BLACK"};
            if(data>=0 && data<colors.length) {
                Material flat=Material.getMaterial(colors[data]+"_STAINED_GLASS_PANE");
                if(flat!=null)return flat;
            }
        }
        return Material.matchMaterial(legacy);
    }
    static ItemStack icon(Material type, short data) {
        if(type.name().endsWith("_STAINED_GLASS_PANE") || data==0)return new ItemStack(type);
        return new ItemStack(type,1,data);
    }
    private MenuBridge(){}
}
