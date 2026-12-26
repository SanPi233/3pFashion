package sanpi.fashion;
import static org.junit.Assert.*;
import static sanpi.fashion.VisitTracker.Event.*;
import java.util.*;
import org.junit.Test;
import org.bukkit.configuration.file.YamlConfiguration;

public class VisitTrackerTest {
    final VisitTracker visits=new VisitTracker();
    final UUID a=UUID.randomUUID(),b=UUID.randomUUID(),n=UUID.randomUUID(),m=UUID.randomUUID();
    private VisitTracker.Event scan(UUID viewer, UUID npc,double d,boolean sight,long now){
        return visits.update(viewer,npc,d*d,4,6,sight,now,60000);
    }
    @Test public void independent() {
        assertEquals(NONE,scan(a,n,4.01,true,0));
        assertEquals(NONE,scan(a,n,4,false,1));
        assertEquals(ENTER,scan(a,n,4,true,2));
        assertEquals(ENTER,scan(b,n,3,true,3));
        assertEquals(ENTER,scan(a,m,3,true,4));
        assertEquals(NONE,scan(a,n,5.99,true,1000));
        assertEquals(NONE,scan(a,n,3,true,61000));
        assertEquals(LEAVE,scan(a,n,6,true,62000));
        assertEquals(ENTER,scan(a,n,3,true,62001));
    }
    @Test public void reenterDuringCooldownNeedsNewVisit() {
        assertEquals(ENTER,scan(a,n,2,true,1000));
        assertEquals(LEAVE,scan(a,n,6,true,2000));
        assertEquals(NONE,scan(a,n,2,true,3000));
        assertEquals(NONE,scan(a,n,2,true,61000));
        assertEquals(NONE,scan(a,n,6,true,62000));
        assertEquals(ENTER,scan(a,n,4,true,63000));
    }
    @Test public void reconnectAndUnload() {
        assertEquals(ENTER,scan(a,n,1,true,1));
        visits.retain(a,Collections.emptySet(),100);
        assertEquals(NONE,scan(a,n,1,true,101));
        visits.retain(a,Collections.emptySet(),103);
        visits.prune(60001);
        assertEquals(ENTER,scan(a,n,1,true,60001));
    }
    @Test public void nameAndId()throws Exception {
        YamlConfiguration cfg=new YamlConfiguration();
        cfg.set("names.时装-守卫.model","样例 1");
        cfg.set("npcs.17.model","单独款");
        NpcRules rules=new NpcRules();
        rules.load(cfg,java.util.logging.Logger.getAnonymousLogger());
        assertEquals("样例 1",rules.find(1,"§a时 装-　守&b卫").model);
        assertEquals("单独款",rules.find(17,"时装-守卫").model);
        assertNull(rules.find(6,"假时装-守卫"));
    }
}
