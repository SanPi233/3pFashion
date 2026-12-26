package sanpi.fashion;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import sanpi.fashion.WardrobeLayout.Slot;
import sanpi.fashion.WardrobeStore.Piece;
import sanpi.fashion.WardrobeStore.Snapshot;

import java.util.*;

/** A view is never an item store. Every top cell is a disposable, non-extractable icon. */
final class WardrobeMenu implements Listener {
    private static final class Page implements InventoryHolder {
        final UUID viewer, owner;
        final boolean readOnly;
        final WardrobeLayout layout;
        final Inventory inventory;
        Snapshot rendered;
        String recovery;
        int shopButton=-1;

        Page(Player viewer, Player owner, boolean readOnly, WardrobeLayout layout) {
            this.viewer = viewer.getUniqueId();
            this.owner = owner.getUniqueId();
            this.readOnly = readOnly;
            this.layout = layout;
            String title = readOnly ? "§8时装栏 · " + owner.getName() : color(layout.title);
            inventory = Bukkit.createInventory(this, layout.size, title);
        }

        @Override public Inventory getInventory() { return inventory; }
    }

    private final Wardrobe wardrobe;
    private final Map<UUID, Page> pages = new HashMap<>();

    WardrobeMenu(Wardrobe wardrobe) { this.wardrobe = wardrobe; }

    boolean show(Player viewer, Player owner, Snapshot state, boolean readOnly) {
        Page page = new Page(viewer, owner, readOnly, wardrobe.layout());
        render(page, owner, state);
        InventoryView view = viewer.openInventory(page.inventory);
        if (!MenuBridge.owns(view,page)) return false;
        if (page.layout != wardrobe.layout() || !wardrobe.current(owner, state)) {
            viewer.closeInventory();
            return false;
        }
        pages.put(page.viewer, page);
        return true;
    }

    void refresh(Player owner, Snapshot state) {
        for (Page page : new ArrayList<>(pages.values())) {
            if (page.owner.equals(state.owner)) render(page, owner, state);
        }
    }

    void closeAll() {
        for (Page page : new ArrayList<>(pages.values())) close(page);
    }

    void closeFor(UUID id) {
        for (Page page : new ArrayList<>(pages.values()))
            if (page.owner.equals(id) || page.viewer.equals(id)) close(page);
    }

    private void close(Page page) {
        pages.remove(page.viewer, page);
        Player viewer = Bukkit.getPlayer(page.viewer);
        if (viewer != null && MenuBridge.owns(viewer,page))
            viewer.closeInventory();
    }

    private void render(Page page, Player owner, Snapshot state) {
        WardrobeLayout layout = page.layout;
        Inventory inventory = page.inventory;
        if (page.rendered == null) {
            ItemStack filler = icon(layout.filler, layout.fillerData, " ", Collections.emptyList());
            for (int i = 0; i < layout.size; i++) inventory.setItem(i, filler);
            int button=layout.size-5;
            if(!page.readOnly && !layout.byPosition.containsKey(button) && wardrobe.plugin.shop.entry(owner)){
                page.shopButton=button;
                boolean store=wardrobe.plugin.shop.canOpen(owner,false);
                inventory.setItem(button,icon(store?Material.EMERALD:Material.BOOK,(short)0,
                        store?text("shop","&a时装商城"):text("collection","&a我的收藏"),
                        store?Arrays.asList(text("open-shop","&7左键浏览"),text("open-owned","&7右键查看收藏"))
                                :Collections.singletonList(text("open-collection","&7左键查看收藏"))));
            }
        }
        for (Slot slot : layout.byId.values()) {
            Piece piece = state.items.get(slot.id);
            if (page.rendered != null && piece == page.rendered.items.get(slot.id)) continue;
            if (piece == null) {
                List<String> lore = new ArrayList<>();
                if (!page.readOnly) {
                    if (!wardrobe.allowed(owner, slot)) lore.add(text("locked", "&c未解锁"));
                    else {
                        lore.add(text("place", "&7左键放入一件时装"));
                        lore.add(text("quick", "&7Shift+左键背包物品快速穿戴"));
                    }
                }
                inventory.setItem(slot.position, icon(slot.material, slot.data, slot.name, lore));
            } else {
                // Adding instructions to a presentation copy must not touch the stored NBT.
                ItemStack copy = piece.collection()?wardrobe.plugin.shop.icon(piece.skin):piece.copy();
                // A legacy lore match has no skin tag. Supply one only for the client-side icon.
                if (!piece.collection() && piece.skin != null && wardrobe.plugin.category(piece.skin) != null
                        && wardrobe.plugin.readExactSkin(copy) == null)
                    copy = wardrobe.plugin.writeSkin(copy, piece.skin);
                ItemMeta meta = copy.getItemMeta();
                List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                if (!lore.isEmpty()) lore.add(" ");
                if (!wardrobe.usable(owner, slot, piece)) {
                    lore.add(color(slot.name) + text("inactive-label", " &c已停用"));
                } else {
                    lore.add(color(slot.name) + (piece.hidden ? text("hidden", " &c已隐藏") : ""));
                    if (!page.readOnly) lore.add(piece.hidden ? text("show", "&7右键显示") : text("hide", "&7右键隐藏"));
                }
                if (!page.readOnly) lore.add(piece.collection()?text("unbind","&7左键放回收藏"):text("take", "&7左键取下或替换"));
                meta.setLore(lore);
                copy.setItemMeta(meta);
                inventory.setItem(slot.position, copy);
            }
        }
        page.recovery = null;
        for (String key : state.items.keySet()) {
            if (!layout.byId.containsKey(key)) { page.recovery = key; break; }
        }
        if (page.recovery != null) {
            String name = state.items.get(page.recovery).skin;
            List<String> lore = new ArrayList<>();
            if (name != null) lore.add("§7" + name);
            if (!page.readOnly) lore.add(state.items.get(page.recovery).collection()
                    ?text("unbind","&7左键放回收藏"):text("recover-click", "&7左键取回一件"));
            inventory.setItem(layout.recoveryPosition(), icon(Material.CHEST, (short) 0,
                    text("recover", "&e旧槽位物品"), lore));
        } else if (page.rendered != null && page.rendered.items.size() != state.items.size()) {
            inventory.setItem(layout.recoveryPosition(),
                    icon(layout.filler, layout.fillerData, " ", Collections.emptyList()));
        }
        page.rendered = state;
    }

    private String text(String key, String fallback) { return wardrobe.plugin.wardrobeText(key, fallback); }

    private static String color(String text) { return ChatColor.translateAlternateColorCodes('&', text); }

    private static ItemStack icon(Material type, short data, String label, List<String> lore) {
        ItemStack stack = MenuBridge.icon(type, data);
        ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(color(label));
        if (!lore.isEmpty()) meta.setLore(lore);
        meta.addItemFlags(org.bukkit.inventory.ItemFlag.values());
        stack.setItemMeta(meta);
        return stack;
    }

    static boolean empty(ItemStack stack) {
        return stack == null || stack.getType() == Material.AIR || stack.getAmount() <= 0;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void click(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof Page)) return;
        Page page = (Page) holder;
        event.setCancelled(true);
        if (page.readOnly || !(event.getWhoClicked() instanceof Player)) return;
        Player p = (Player) event.getWhoClicked();
        if (pages.get(p.getUniqueId()) != page || !MenuBridge.owns(p,page) ||
                page.layout != wardrobe.layout() || !wardrobe.current(p, page.rendered) ||
                !p.hasPermission(Wardrobe.USE) || p.getGameMode() == GameMode.SPECTATOR) return;
        int raw = event.getRawSlot();
        if (raw < 0) return;
        ClickType click = event.getClick();
        if (click != ClickType.LEFT && click != ClickType.RIGHT && click != ClickType.SHIFT_LEFT) return;
        if (event.getAction() == InventoryAction.COLLECT_TO_CURSOR || event instanceof InventoryCreativeEvent) return;
        boolean carrying = !empty(p.getItemOnCursor());
        if (raw >= page.layout.size) {
            int index = event.getSlot();
            if (raw >= page.layout.size + 36 || index < 0 || index >= 36) return;
            if (click == ClickType.SHIFT_LEFT) {
                if (!carrying) wardrobe.equip(p, page.rendered, null, index);
            } else if (event.getAction() != InventoryAction.MOVE_TO_OTHER_INVENTORY) {
                // Ordinary left/right clicks can only rearrange the player's own inventory.
                event.setCancelled(false);
            }
            return;
        }
        if (raw==page.shopButton) {
            if (!carrying && (click==ClickType.LEFT||click==ClickType.RIGHT))
                Bukkit.getScheduler().runTask(wardrobe.plugin,()->{
                    if (pages.get(p.getUniqueId())==page && MenuBridge.owns(p,page))
                        wardrobe.plugin.shop.open(p,click==ClickType.RIGHT||!wardrobe.plugin.shop.canOpen(p,false));
                });
            return;
        }
        if (page.recovery != null && raw == page.layout.recoveryPosition()) {
            if (!carrying && click == ClickType.LEFT) wardrobe.take(p, page.rendered, page.recovery);
            return;
        }
        Slot slot = page.layout.byPosition.get(raw);
        if (slot == null) return;
        if (carrying) {
            if (click == ClickType.LEFT) wardrobe.equip(p, page.rendered, slot, -1);
        } else if (click == ClickType.RIGHT) {
            wardrobe.toggle(p, page.rendered, slot);
        } else {
            wardrobe.take(p, page.rendered, slot.id);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void drag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof Page) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void close(InventoryCloseEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof Page) pages.remove(event.getPlayer().getUniqueId(), holder);
    }
}
