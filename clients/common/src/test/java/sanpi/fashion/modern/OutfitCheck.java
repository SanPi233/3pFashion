package sanpi.fashion.modern;

import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

public class OutfitCheck {
    public static void main(String[] args) throws Exception {
        int models=0, skipped=0, max=0, groups=0, failures=0;
        long vertices=0, icons=0;
        Map<String,Integer> formats=new TreeMap<>();
        try(Stream<Path> walk=Files.walk(Path.of(args[0]))) {
            for(Path p:walk.filter(Files::isRegularFile).sorted().toList()) {
                String fn=p.getFileName().toString();
                String ext=fn.substring(fn.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
                if(!Set.of("armour","dragonarmourers","bbmodel").contains(ext)) { skipped++;continue; }
                try {
                    Outfit outfit=Outfit.decode(ext,Files.readAllBytes(p));
                    if (outfit.icon!=null && outfit.icon.length>0) icons++;
                    int count=0;
                    for(var group:outfit.batches) {
                        if(group.transform()!=null) {
                            if(!group.transform().pose(.33F,true).isFinite()||!group.transform().pose(.72F,false).isFinite())
                                throw new IllegalArgumentException("Invalid transform");
                        }
                        if(group.vertices().length%(4*Outfit.STRIDE)!=0)throw new IllegalArgumentException("Partial quad");
                        count+=group.vertices().length/Outfit.STRIDE;
                    }
                    if(count==0)throw new IllegalArgumentException("Empty model");
                    if(outfit.icon==null)System.out.println("Icon deferred "+(models+1)+" "+ext+" vertices="+count+" groups="+outfit.batches.size()+" bytes="+outfit.bytes+" textures="+outfit.textures.size());
                    models++;groups+=outfit.batches.size();max=Math.max(max,count);vertices+=count;
                    formats.merge(ext,1,Integer::sum);
                } catch(Exception e) {
                    failures++;
                    if(failures<=10) System.err.println("file "+(failures+models)+" "+ext+" "+e);
                }
            }
        }
        System.out.println("render-check "+formats+" total="+models+" icons="+icons+" failed="+failures+" skipped="+skipped+" groups="+groups+" vertices="+vertices+" largest="+max);
        if(failures!=0||models==0||icons==0||args.length>1&&models!=Integer.parseInt(args[1])) throw new AssertionError("Model check failed");
    }
}
