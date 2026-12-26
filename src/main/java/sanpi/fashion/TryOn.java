package sanpi.fashion;

import java.util.*;
import java.util.function.Function;
import java.util.function.LongSupplier;
import sanpi.fashion.model.ModelSelection;

/** Timed overlays apply to the current view only. The wardrobe and item snapshots stay untouched. */
final class TryOn {
    private static final class Model {
        final String skin;
        final long until;
        final boolean shared;
        Model(String name,long end,boolean shared){this.skin=name;this.until=end;this.shared=shared;}
    }
    private final Map<UUID,Model> active=new HashMap<>();
    private final LongSupplier now;
    TryOn(LongSupplier now){this.now=now;}
    void start(UUID id,String skin,int seconds,boolean shared) {
        active.put(id,new Model(skin,now.getAsLong()+seconds*1000L,shared));
    }
    void clear(){active.clear();}
    boolean cancel(UUID id){return active.remove(id)!=null;}
    Set<UUID> expire(){
        Set<UUID> expired=new HashSet<>();long time=now.getAsLong();
        active.entrySet().removeIf(e->{if(time<e.getValue().until)return false;expired.add(e.getKey());return true;});
        return expired;
    }
    String current(UUID owner,UUID viewer) {
        Model model=active.get(owner);
        return model!=null && (model.shared || owner.equals(viewer)) && now.getAsLong()<model.until ? model.skin:null;
    }
    Map<String,String> overlay(UUID owner,UUID viewer,Map<String,String> worn,
                              Function<String,String> category,int maxEffects) {
        String name=current(owner,viewer);
        if(name==null || category.apply(name)==null)return worn;
        Map<String,String> inputs=new LinkedHashMap<>();
        inputs.put("preview:shop",name);
        worn.forEach(inputs::putIfAbsent);
        return ModelSelection.select(inputs,category,Collections.singletonList("preview:shop"),maxEffects);
    }
}
