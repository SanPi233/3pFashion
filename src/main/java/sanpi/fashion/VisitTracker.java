package sanpi.fashion;

import java.util.*;

/** One visit per (viewer, persistent NPC). Main thread, monotonic milliseconds. */
final class VisitTracker {
    enum Event { NONE, ENTER, LEAVE }
    private static final class Visit {
        long until;
        boolean inside, greeted;
    }
    private final Map<UUID,Map<UUID,Visit>> visits=new HashMap<>();

    Event update(UUID viewer,UUID npc,double distance2,double enter,double leave,boolean visible,long now,long cooldown) {
        Map<UUID,Visit> entries=visits.get(viewer);
        Visit v=entries==null?null:entries.get(npc);
        if(distance2>=leave*leave) {
            if(v==null || !v.inside)return Event.NONE;
            v.inside=false;
            return v.greeted&&visible?Event.LEAVE:Event.NONE;
        }
        if(distance2>enter*enter || !visible || (v!=null && v.inside))return Event.NONE;
        if(v==null)v=visits.computeIfAbsent(viewer,k->new HashMap<>()).computeIfAbsent(npc,k->new Visit());
        v.inside=true;
        v.greeted=now>=v.until;
        if(!v.greeted)return Event.NONE;
        v.until=now+cooldown;
        return Event.ENTER;
    }
    void retain(UUID viewer, Set<UUID> present,long now) {
        Map<UUID,Visit> entries=visits.get(viewer);
        if(entries==null)return;
        entries.entrySet().removeIf(e->{
            Visit v=e.getValue();
            if(!present.contains(e.getKey()))v.inside=false;
            return !v.inside && now>=v.until;
        });
        if(entries.isEmpty())visits.remove(viewer);
    }
    void prune(long now) {
        for(UUID id:new ArrayList<>(visits.keySet())) {
            Map<UUID,Visit> entries=visits.get(id);
            entries.values().removeIf(v->!v.inside&&now>=v.until);
            if(entries.isEmpty())visits.remove(id);
        }
    }
}
