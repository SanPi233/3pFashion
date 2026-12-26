package sanpi.fashion;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import sanpi.fashion.WardrobeLayout.Slot;
import sanpi.fashion.WardrobeStore.Piece;
import sanpi.fashion.WardrobeStore.Snapshot;

import java.io.IOException;
import java.util.*;
import java.util.logging.Level;

/** Owns all changes to equipped items on the server thread. No dependency on JW or Core3p. */
final class Wardrobe {
    static final String USE = "3pfashion.use";
    static final String ADMIN = "3pfashion.admin";
    static final String PREFIX = "wardrobe:";

    final FashionPlugin plugin;
    final WardrobeMenu menu;
    private final WardrobeStore store;
    private final Map<UUID, Snapshot> online = new HashMap<>();
    private final Set<UUID> locked = new HashSet<>();
    private final Set<UUID> writing = new HashSet<>();
    // Burst clicks must not trigger unbounded disk flushes on the main thread.
    private final Map<UUID, Long> lastChange = new HashMap<>();
    private boolean closing;
    private WardrobeLayout layout;

    Wardrobe(FashionPlugin plugin, WardrobeStore store, WardrobeLayout layout) {
        this.plugin = plugin;
        this.store = store;
        this.layout = layout;
        this.menu = new WardrobeMenu(this);
    }

    WardrobeLayout layout() { return layout; }

    void reload(WardrobeLayout next) {
        closing = true;
        try {
            menu.closeAll();
            online.clear();
            locked.clear();
            lastChange.clear();
            layout = next;
        } finally {
            closing = false;
        }
    }

    void disable() {
        closing = true;
        menu.closeAll();
        online.clear();
        locked.clear();
        lastChange.clear();
    }

    void quit(UUID id) {
        menu.closeFor(id);
        online.remove(id);
        locked.remove(id);
        lastChange.remove(id);
    }

    private Snapshot snapshot(Player player) {
        UUID id = player.getUniqueId();
        if (closing || !layout.enabled || locked.contains(id) || !player.isOnline()) return null;
        Snapshot state = online.get(id);
        if (state != null) return state;
        try {
            state = store.load(id);
            online.put(id, state);
            return state;
        } catch (IOException | RuntimeException error) {
            protect(id, error);
            return null;
        }
    }

    private void protect(UUID id, Exception error) {
        locked.add(id);
        online.remove(id);
        plugin.invalidate(id);
        plugin.getLogger().log(Level.SEVERE, "时装栏已锁定，请核对存档和背包后再开放 " + id, error);
    }

    boolean open(Player viewer, Player owner, boolean readOnly) {
        if (!viewer.isOnline() || !owner.isOnline() || viewer.isDead() || closing) return false;
        if (!layout.enabled) return reject(viewer, "disabled", "&c时装栏未开放。");
        if (readOnly ? !viewer.hasPermission(ADMIN) :
                (!viewer.equals(owner) || !viewer.hasPermission(USE) || viewer.getGameMode() == GameMode.SPECTATOR))
            return reject(viewer, "forbidden", "&c没有权限打开时装栏。");
        Snapshot state = snapshot(owner);
        if (state == null || writing.contains(owner.getUniqueId())) return unavailable(viewer);
        return menu.show(viewer, owner, state, readOnly);
    }

    Map<String, ItemStack> items(Player player) {
        Snapshot state = snapshot(player);
        if (state == null) return Collections.emptyMap();
        Map<String, ItemStack> copies = new LinkedHashMap<>();
        state.items.forEach((key, piece) -> { if(!piece.collection()) copies.put(key, piece.copy()); });
        return Collections.unmodifiableMap(copies);
    }

    Map<String,String> collectionSlots(Player player) {
        Snapshot state = snapshot(player);
        if (state == null) return Collections.emptyMap();
        Map<String,String> selected = new LinkedHashMap<>();
        state.items.forEach((key, piece) -> { if(piece.collection()) selected.put(key,piece.skin); });
        return Collections.unmodifiableMap(selected);
    }

    Set<String> hidden(Player player) {
        Snapshot state = snapshot(player);
        if (state == null) return Collections.emptySet();
        Set<String> result = new LinkedHashSet<>();
        state.items.forEach((key, piece) -> { if (piece.hidden) result.add(key); });
        return Collections.unmodifiableSet(result);
    }

    void contribute(Player player, Map<String, String> candidates) {
        if (!layout.enabled || !player.hasPermission(USE)) return;
        Snapshot state = snapshot(player);
        if (state == null || state.items.isEmpty()) return;
        for (Slot slot : layout.byId.values()) {
            Piece piece = state.items.get(slot.id);
            if (piece != null && !piece.hidden && usable(player, slot, piece))
                candidates.put(PREFIX + slot.id, piece.skin);
        }
    }

    boolean allowed(Player player, Slot slot) {
        return slot.permission.isEmpty() || player.hasPermission(slot.permission);
    }

    boolean usable(Player player, Slot slot, Piece piece) {
        return piece.skin != null && slot.accepts(plugin.category(piece.skin)) && allowed(player, slot)
                && (!piece.collection() || plugin.shop.owned(player,piece.skin));
    }

    boolean current(Player player, Snapshot state) {
        return !closing && layout.enabled && state != null && state.owner.equals(player.getUniqueId())
                && online.get(state.owner) == state && !writing.contains(state.owner)
                && !locked.contains(state.owner) && player.isOnline() && !player.isDead();
    }

    // A negative index means one real cursor item. Shift-click consumes exactly one inventory item.
    void equip(Player player, Snapshot state, Slot target, int index) {
        PlayerInventory bag = player.getInventory();
        ItemStack source = index < 0 ? player.getItemOnCursor() : bag.getItem(index);
        if (WardrobeMenu.empty(source)) return;
        if (index < 0 && source.getAmount() != 1) {
            reject(player, "one", "&e请放入一件，或 Shift+左键穿戴一件。");
            return;
        }
        String skin = plugin.readSkin(source);
        if (skin == null || plugin.category(skin) == null) {
            reject(player, "invalid", "&c这件物品没有可用的时装模型。");
            return;
        }
        String category = plugin.category(skin);
        if (target == null) {
            for (Slot slot : layout.byId.values()) {
                if (!state.items.containsKey(slot.id) && slot.accepts(category) && allowed(player, slot)) {
                    target = slot;
                    break;
                }
            }
            if (target == null) {
                reject(player, "no-slot", "&e没有合适的空槽位。");
                return;
            }
        }
        if (!allowed(player, target)) {
            reject(player, "no-permission", "&c你没有该槽位的使用权限。");
            return;
        }
        if (!target.accepts(category)) {
            reject(player, "wrong-slot", "&c这件时装不适合该槽位。");
            return;
        }
        for (Piece piece : state.items.values()) {
            if (skin.equals(piece.skin)) {
                reject(player, "duplicate", "&e这件时装已经穿戴。");
                return;
            }
        }
        if (!bindingAllowed(player, source)) return;
        Piece previous = state.items.get(target.id);
        boolean returnPhysical = previous != null && !previous.collection();
        int destination = returnPhysical ? freeCell(bag) : -1;
        if (returnPhysical && destination < 0) {
            full(player);
            return;
        }
        Piece item;
        try {
            item = store.capture(source);
        } catch (IOException | RuntimeException error) {
            plugin.getLogger().log(Level.WARNING, "时装物品无法安全保存，保留原物品", error);
            reject(player, "invalid-data", "&c无法保存这件时装，请联系管理员。");
            return;
        }
        // No inventory callbacks, commands, drops or deferred changes between validation and handoff.
        ItemStack remainder = source.clone();
        remainder.setAmount(source.getAmount() - 1);
        boolean equipped = change(player, state, target.id, item, () -> {
            if (index < 0) player.setItemOnCursor(null);
            else bag.setItem(index, remainder.getAmount() > 0 ? remainder : null);
            if (returnPhysical) bag.setItem(destination, previous.copy());
            player.saveData();
        });
        if (equipped && returnPhysical) hintIfHeld(player, destination);
    }

    boolean collectionReady(Player player) {
        return current(player, snapshot(player));
    }

    boolean canWear(Player player, String category) {
        if (!layout.enabled || !player.hasPermission(USE) || player.isDead() ||
                player.getGameMode()==GameMode.SPECTATOR || category==null) return false;
        for (Slot slot : layout.byId.values()) if(slot.accepts(category) && allowed(player,slot)) return true;
        return false;
    }

    /** Permanent unlocks are references, never item grants. Never displace a real item. */
    boolean wearOwned(Player player, String name, String slotId) {
        String category=plugin.category(name);
        if (!canWear(player,category) || !plugin.shop.owned(player,name))
            return reject(player,"unusable","&c暂时不能穿戴这件时装。");
        Snapshot state=snapshot(player);
        if (state==null) return unavailable(player);
        Slot empty=null, occupied=null;
        for (Slot slot : layout.byId.values()) {
            if (slotId!=null && !slotId.equals(slot.id)) continue;
            if(!slot.accepts(category) || !allowed(player,slot)) continue;
            Piece piece=state.items.get(slot.id);
            if(piece==null) {if(empty==null)empty=slot;}
            else if(piece.collection() && occupied==null) occupied=slot;
        }
        Slot target=empty!=null?empty:occupied;
        for(Map.Entry<String,Piece> entry:state.items.entrySet()) {
            Piece piece=entry.getValue();
            if(!name.equals(piece.skin))continue;
            Slot existing=layout.byId.get(entry.getKey());
            if(!piece.collection() || existing==null || !usable(player,existing,piece) ||
                    (slotId!=null && !entry.getKey().equals(slotId)))
                return reject(player,"duplicate","&e这件时装已经穿戴。");
            return !piece.hidden || change(player,state,existing.id,piece.toggle(),null);
        }
        if(target==null)return reject(player,"occupied","&e请先取下对应槽位的实物。");
        return change(player,state,target.id,Piece.owned(name,false),null);
    }

    void take(Player player, Snapshot state, String key) {
        Piece item = state.items.get(key);
        if (item == null) return;
        if(item.collection()){
            change(player,state,key,null,null);
            return;
        }
        int destination = freeCell(player.getInventory());
        if (destination < 0) {
            full(player);
            return;
        }
        boolean taken = change(player, state, key, null, () -> {
            player.getInventory().setItem(destination, item.copy());
            player.saveData();
        });
        if (taken) hintIfHeld(player, destination);
    }

    void toggle(Player player, Snapshot state, Slot slot) {
        Piece item = state.items.get(slot.id);
        if (item == null) return;
        if (!usable(player, slot, item)) {
            reject(player, "inactive", "&e此槽位已停用，请左键取回。");
            return;
        }
        change(player, state, slot.id, item.toggle(), null);
    }

    private boolean change(Player owner, Snapshot state, String key, Piece item, Runnable transfer) {
        UUID id = owner.getUniqueId();
        if (!current(owner, state) || !owner.hasPermission(USE)) return false;
        long now = System.nanoTime();
        Long previous = lastChange.get(id);
        if (previous != null && now - previous < 100_000_000L)
            return reject(owner, "too-fast", "&e操作太快，请稍后再试。");
        if (!writing.add(id)) return false;
        Snapshot next;
        try {
            next = store.change(state, key, item, transfer);
            online.put(id, next);
            lastChange.put(id, now);
            plugin.invalidate(id);
        } catch (WardrobeStore.CapacityException ex) {
            return reject(owner, "capacity", "&e时装栏容量已满，请先取回物品。");
        } catch (IOException | RuntimeException ex) {
            protect(id, ex);
            unavailable(owner);
            Bukkit.getScheduler().runTask(plugin, () -> menu.closeFor(id));
            return false;
        } finally {
            writing.remove(id);
        }
        menu.refresh(owner, next);
        return true;
    }

    void hintIfHeld(Player player, int slot) {
        if (player.getInventory().getHeldItemSlot() == slot && plugin.getConfig().getBoolean("sources.main-hand", true))
            player.sendMessage(plugin.wardrobeText("held", "&e物品已放到主手，切换手持物可取消手持显示。"));
    }

    /** Keep a removed cosmetic out of the active hand whenever possible. The hand is a skin source. */
    static int freeCell(PlayerInventory inventory) {
        ItemStack[] cells = inventory.getStorageContents();
        for (int i = 9; i < cells.length; i++) if (WardrobeMenu.empty(cells[i])) return i;
        int held = inventory.getHeldItemSlot();
        for (int i = 0; i < Math.min(9, cells.length); i++)
            if (i != held && WardrobeMenu.empty(cells[i])) return i;
        return held >= 0 && held < cells.length && WardrobeMenu.empty(cells[held]) ? held : -1;
    }

    private boolean bindingAllowed(Player player, ItemStack item) {
        Plugin bind = Bukkit.getPluginManager().getPlugin("ItemBind");
        if (bind == null || !bind.isEnabled()) return true;
        try {
            Object config = bind.getClass().getMethod("getConfigBridge").invoke(bind);
            if (player.isOp() && Boolean.TRUE.equals(config.getClass().getMethod("isImmediateBindSkipOpCheck").invoke(config)))
                return true;
            Object service = bind.getClass().getMethod("getBindService").invoke(bind);
            if (Boolean.TRUE.equals(service.getClass().getMethod("hasNeedBindLore", ItemStack.class).invoke(service, item)))
                return reject(player, "need-bind", "&c请先绑定这件时装。");
            if (Boolean.TRUE.equals(service.getClass().getMethod("isForeignBoundItem", Player.class, ItemStack.class)
                    .invoke(service, player, item)))
                return reject(player, "bound", "&c这件时装已绑定其他玩家。");
            return true;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "ItemBind 校验不可用，未穿戴", ex);
            return reject(player, "bind-error", "&c暂时无法检查物品绑定，请稍后再试。");
        }
    }

    private void full(Player p) { reject(p, "full", "&c请在背包留一个空格。"); }

    private boolean unavailable(Player p) {
        return reject(p, "unavailable", "&c时装栏暂不可用，请联系管理员。");
    }

    private boolean reject(Player p, String key, String fallback) {
        p.sendMessage(plugin.wardrobeText(key, fallback));
        return false;
    }
}
