package sanpi.fashion;

import java.util.*;
import java.util.logging.Logger;
import org.bukkit.ChatColor;
import org.bukkit.configuration.ConfigurationSection;

final class NpcRules {
    static final class Rule {
        final String model, greet, click, goodbye;
        final double enter,leave;
        final long cooldown;
        final boolean face,sight;
        Rule(ConfigurationSection s) {
            model=s.getString("model","");
            greet=s.getBoolean("greeting.enabled",false)?s.getString("greeting.animation","greet"):"";
            click=s.getString("interaction.right-click","");
            goodbye=s.getString("interaction.goodbye","");
            enter=s.getDouble("greeting.enter-distance",4);
            leave=s.getDouble("greeting.leave-distance",6);
            double seconds=s.getDouble("greeting.cooldown",60);
            if(!(enter>0&&enter<leave&&leave<=96&&seconds>=0&&seconds<=86400))
                throw new IllegalArgumentException("距离或冷却越界");
            cooldown=Math.round(seconds*1000);
            face=s.getBoolean("greeting.face-player",true);
            sight=s.getBoolean("greeting.require-line-of-sight",true);
        }
    }
    final Map<Integer,Rule> ids=new HashMap<>();
    final Map<String,Rule> names=new HashMap<>();
    static String normalize(String raw) {
        return ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&',raw)).replaceAll("[\\s\\p{Z}]+","");
    }
    void load(ConfigurationSection cfg, Logger log) {
        names.clear(); ids.clear();
        for(String key:Arrays.asList("names","npcs")) {
            ConfigurationSection root=cfg.getConfigurationSection(key);
            if(root==null)continue;
            for(String name:root.getKeys(false))try {
                ConfigurationSection section=root.getConfigurationSection(name);
                if(section==null)throw new IllegalArgumentException("缺少配置段");
                Rule rule=new Rule(section);
                if("npcs".equals(key))ids.put(Integer.parseInt(name),rule);
                else names.put(normalize(name),rule);
            } catch(IllegalArgumentException bad) {
                log.warning("跳过无效 NPC 配置 "+name+" "+bad.getMessage());
            }
        }
    }
    Rule find(int id,String name) {
        return ids.containsKey(id)?ids.get(id):names.get(normalize(name));
    }
}
