package sanpi.fashion.model;
import java.util.*;
import java.util.function.Function;

/** Stable slot precedence, exact-name deduplication, one winner per exclusive category. */
public final class ModelSelection {
    public static LinkedHashMap<String,String> select(Map<String,String> input,Function<String,String> group,List<String> order,int maxEffects){
        List<Map.Entry<String,String>> entries=new ArrayList<>(input.entrySet());
        entries.sort(Comparator.comparingInt(e->rank(e.getKey(),order)));
        LinkedHashMap<String,String> out=new LinkedHashMap<>();Set<String> names=new HashSet<>(),groups=new HashSet<>();int effects=0;
        for(Map.Entry<String,String> e:entries){String name=e.getValue(),g=group.apply(name);if(g==null||names.contains(name))continue;
            if("weapon".equals(g))g="weapon:"+(isOffHand(e.getKey())?"left":"right");
            if("effect".equals(g)){if(effects>=maxEffects)continue;effects++;}
            else if(!groups.add(g))continue;
            names.add(name);out.put(e.getKey(),name);
        }return out;
    }
    public static boolean isOffHand(String slot){return "off-hand".equals(slot)||"wardrobe:off-hand".equals(slot);}
    private static int rank(String slot,List<String> order){for(int i=0;i<order.size();i++){String rule=order.get(i);if(rule.equals(slot)||(rule.endsWith(":*")&&slot.startsWith(rule.substring(0,rule.length()-1))))return i;}return order.size();}
}
