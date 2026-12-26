package sanpi.fashion;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.*;

/** Storage keys are independent of inventory positions. A bad reload never changes a live layout. */
final class WardrobeLayout {
    static final class Slot {
        final String id, name, permission;
        final int position;
        final Material material;
        final short data;
        final Set<String> categories;

        Slot(String id, ConfigurationSection section, int size) {
            if (!id.matches("[a-z0-9][a-z0-9_-]{0,31}")) throw bad("槽位 ID 无效 " + id);
            this.id = id;
            position = integer(section, "position", 0, size - 2);
            name = required(section, "name");
            material = icon(section);
            data = damage(section);
            permission = optional(section, "permission");
            List<?> raw = section.getList("accepts");
            if (raw == null || raw.isEmpty()) throw bad(id + " 缺少 accepts");
            Set<String> allowed = new LinkedHashSet<>();
            for (Object value : raw) {
                if (!(value instanceof String) || ((String) value).trim().isEmpty())
                    throw bad(id + " 的 accepts 必须为类别名列表");
                allowed.add((String) value);
            }
            categories = Collections.unmodifiableSet(allowed);
        }

        boolean accepts(String category) {
            return category != null && categories.contains(category);
        }
    }

    final boolean enabled;
    final String title;
    final int size;
    final Material filler;
    final short fillerData;
    final Map<String, Slot> byId;
    final Map<Integer, Slot> byPosition;

    static WardrobeLayout load(File file) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file);
        return new WardrobeLayout(yaml);
    }

    WardrobeLayout(ConfigurationSection config) {
        if (config.contains("enabled") && !config.isBoolean("enabled")) throw bad("enabled 应为 true 或 false");
        enabled = config.getBoolean("enabled", true);
        title = required(config, "title");
        if (title.length() > 32) throw bad("标题含颜色代码最多 32 个字符");
        size = 9 * integer(config, "rows", 1, 6);
        ConfigurationSection frame = section(config, "filler");
        filler = icon(frame);
        fillerData = damage(frame);
        ConfigurationSection slots = section(config, "slots");
        Map<String, Slot> named = new LinkedHashMap<>();
        Map<Integer, Slot> positions = new HashMap<>();
        for (String id : slots.getKeys(false)) {
            Slot slot = new Slot(id, section(slots, id), size);
            if (positions.put(slot.position, slot) != null) throw bad("重复位置 " + slot.position);
            named.put(id, slot);
        }
        if (named.isEmpty()) throw bad("至少需要一个槽位");
        byId = Collections.unmodifiableMap(named);
        byPosition = Collections.unmodifiableMap(positions);
    }

    int recoveryPosition() { return size - 1; }

    static List<String> withPriority(List<String> configured) {
        List<String> order = new ArrayList<>(configured);
        if (order.stream().noneMatch(s -> s.startsWith(Wardrobe.PREFIX))) order.add(0, "wardrobe:*");
        return order.subList(0, Math.min(32, order.size()));
    }

    private static IllegalArgumentException bad(String reason) {
        return new IllegalArgumentException("wardrobe.yml: " + reason);
    }

    private static ConfigurationSection section(ConfigurationSection parent, String key) {
        ConfigurationSection s = parent.getConfigurationSection(key);
        if (s == null) throw bad("缺少配置段 " + key);
        return s;
    }

    private static String required(ConfigurationSection s, String key) {
        if (!s.isString(key) || s.getString(key).trim().isEmpty()) throw bad(s.getCurrentPath() + "." + key + " 不能为空");
        return s.getString(key);
    }

    private static String optional(ConfigurationSection s, String key) {
        return s.contains(key) ? required(s, key).trim() : "";
    }

    private static int integer(ConfigurationSection s, String key, int min, int max) {
        int value = s.getInt(key);
        if (!s.isInt(key) || value < min || value > max)
            throw bad(s.getCurrentPath() + "." + key + " 应在 " + min + " 到 " + max + " 之间");
        return value;
    }

    private static Material icon(ConfigurationSection s) {
        Material m = MenuBridge.material(required(s, "material"), damage(s));
        if (m == null || m == Material.AIR || !m.isItem()) throw bad("无效图标 " + s.getCurrentPath());
        return m;
    }

    private static short damage(ConfigurationSection s) {
        return s.contains("data") ? (short) integer(s, "data", 0, Short.MAX_VALUE) : 0;
    }
}
