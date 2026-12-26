package sanpi.fashion;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;
import java.lang.reflect.Method;
import java.util.*;
import java.util.logging.Logger;

/** Optional dependency. Resolve only the public Citizens API. Never identify a player by name or metadata. */
final class CitizensBridge {
    static final class Entry {
        final int id;
        final UUID persistent;
        final String name;
        final LivingEntity entity;
        Entry(int id, UUID persistent, String name, LivingEntity entity) {
            this.id=id; this.persistent=persistent; this.name=name; this.entity=entity;
        }
    }
    private Plugin owner;
    private Method registry, getEntity, getUUID, getId, getName, isSpawned;
    private boolean warned;

    Map<UUID,Entry> snapshot(Logger log) {
        Plugin plugin=Bukkit.getPluginManager().getPlugin("Citizens");
        if(plugin==null || !plugin.isEnabled())return Collections.emptyMap();
        try {
            if(plugin!=owner) {
                ClassLoader cl=plugin.getClass().getClassLoader();
                Class<?> api=cl.loadClass("net.citizensnpcs.api.CitizensPlugin");
                Class<?> npc=cl.loadClass("net.citizensnpcs.api.npc.NPC");
                registry=api.getMethod("getNPCRegistry");
                getEntity=npc.getMethod("getEntity");
                getUUID=npc.getMethod("getUniqueId");
                getName=npc.getMethod("getFullName");
                getId=npc.getMethod("getId");
                isSpawned=npc.getMethod("isSpawned");
                owner=plugin;
            }
            Map<UUID,Entry> result=new LinkedHashMap<>();
            for(Object npc:(Iterable<?>)registry.invoke(plugin)) {
                if(!Boolean.TRUE.equals(isSpawned.invoke(npc)))continue;
                Entity e=(Entity)getEntity.invoke(npc);
                if(!(e instanceof LivingEntity)||e.isDead()||!e.isValid())continue;
                UUID stable=(UUID)getUUID.invoke(npc);
                String name=(String)getName.invoke(npc);
                if(stable!=null && name!=null)result.put(e.getUniqueId(),
                    new Entry((Integer)getId.invoke(npc),stable,name,(LivingEntity)e));
            }
            warned=false;
            return result;
        } catch(ReflectiveOperationException | RuntimeException | LinkageError ex) {
            if(!warned) log.warning("Citizens 注册表读取失败，暂停人形 NPC 接入，普通时装仍可用。"+ex);
            warned=true;
            return Collections.emptyMap();
        }
    }
}
